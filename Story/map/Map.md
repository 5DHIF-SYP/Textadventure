# School map — HTBLA Kaindorf

Edit the diagram inside the matching floor section to change the in-game map. Keep each diagram inside its fenced text block; the backend serves the latest file contents whenever a player opens the map.

## Map editing rules

- Edit only the diagram inside a floor's `text` block. Keep the floor heading and both fence lines unchanged.
- Use a monospace editor and UTF-8. Do not use tabs. Preserve leading spaces: they align the drawing to the numbered x-axis.
- EG uses x coordinates `00`–`47` and y rows `0`–`39`. OG uses x `00`–`46` and y `0`–`7`. Each x field occupies three character columns. Keep one interior drawing row per y coordinate and keep y labels unique and ascending.
- To remove a field row, remove its interior row and its corresponding border row, then renumber every row south of it so the labels still match the compressed coordinates. Do not just delete the printed y number.
- Heavy lines (`━ ┃ ┏ ┓ ┗ ┛ ╋`) are walls. Light lines (`─ │ ┌ ┐ └ ┘ ┼`) separate adjacent hallway fields. Use `#` for a door through a wall. Keep room names inside their enclosed room; keep corridor cells blank unless marked as the start.
- Mark the start field with `@` in its three-column cell, replacing blank interior space and preserving all wall/divider glyphs. There must be exactly one `@` in EG or OG; `world.yaml` must point at the same floor and x/y coordinate.
- Use `==` for a stair field. Floors are separate grids; a stair connection must be represented on both floors at matching stair locations.

The live map panel displays these diagrams. **The backend does not yet derive gameplay rooms, tiles, or connections from the ASCII drawing**; those still come from `Story/content-yaml/rooms.yaml`. Keep both sources consistent until the Java map generator is implemented.

## Erdgeschoss (EG)

```text
        N
        ▲
   W ◄  ┼  ► O
        ▼
        S

      00 01 02 03 04 05 06 07 08 09 10 11 12 13 14 15 16 17 18 19 20 21 22 23 24 25 26 27 28 29 30 31 32 33 34 35 36 37 38 39 40 41 42 43 44 45 46 47
                                                                                                           ┏━━┓  ┏━━┯━━┯━━┯━━┯━━┯━━┯━━┓  ┏━━━━━┓
  0                                                                                                        ┃  ┃  ┃  │  │  │  │  │  │  ┃  ┃     ┃
                                                                                                        ┏━━┛  ┣━━╃──┼──┼──┼──┼──┼──╆##┫  ┃     ┃
  1                                                                                                     ┃ U01 ┃  │  │  │  │  │  │  #03┃  ┃ U04 ┃
                                                                                                        ┣##┓  ┠──╆━━╈##╈##╈##╈━━┷##╋##┫  ┃     ┃
  2                                                                                                     ┃  #  #  ┃  ┃05┃06┃07┃ U08 ┃09┃  ┃     ┃
                                                                                                        ┠──╊━━┻##┛  ┗━━┻━━┻━━┻━━━━━┻━━┻━━┻##━━━┫
  3                                                                                                     ┃  #                                   ┃
                                                                                                        ┠──┨                                   ┃
  4                                                                                                     ┃  ┃                                   ┃
                                                                                                        ┠──┨                                ┏━━┛
  5                                                                                                     ┃  ┃            Turnsaal            ┃
                                                                                                        ┠──┨                                ┃
  6                                                                                                     ┃  ┃                                ┃
                                                                                                        ┠──┨                                ┗━━┓
  7                                                                                                     ┃  ┃                                   ┃
                                                                                                        ┠──┨           ┏━━┳━━┯━━┯━━┯━━┯━━┯━━┳━━┛
  8                                                                                                     ┃  ┃           ┃V5#  │  │  │  │  │  ┃
                                            ┏━━┓     ┏━━━━━┓              ┏━━━━━┓     ┏━━┓              ┠──╊━━┳━━┳━━┳━━╋━━╋━━╈━━┷━━╈━━╅──╆━━┛
  9                                         ┃  ┃     ┃     ┃              ┃     ┃     ┃  ┃              ┃  ┃Az┃V1┃V2┃V3┃V4┃V6┃ Gym ┃  ┃  ┃
              ┏━━┓                          ┠──╄━━┯━━┫     ┃              ┃     ┣━━┯━━╃──╄━━┓           ┠──╄##╇##╇##╇##╇##╇##╇━━┯##╇━━╃──╄━━┯━━┓
 10           ┃  ┃                          ┃  │  │  #EP28 ┃              ┃EP17 #  │  │  │  ┃           ┃  │  │  │  │  │  │  │  │  │  │  │  │  ┃
              ┠──╄━━┯━━┳━━━━━┓              ┣##┷━━╅──┨     ┃              ┃     ┠──╆━━┷━━╈━━┛           ┣━━┷━━┷━━╅──┼──╆━━╈##╈━━┷━━┷━━╈##╈━━┷━━┛
 11           ┃  │  │  ┃     ┃              ┃     ┃  ┃     ┃              ┃     ┃  #     ┃              ┃        ┃  │  ┃  ┃11┃        ┃10┃
              ┣##┷━━╅──┨     ┃              ┃     ┠──╊━━━━━┫              ┣━━━━━╉──┨     ┃              ┃        ┠──┼──┨  ┗━━┛        ┗━━┛
 12           ┃     ┃  ┃EP36 ┃              ┃EP25 ┃  #     ┃              ┃     #  ┃EP16 ┃              ┃        ┃  │  ┃
              ┃EP35 ┠──┨     ┃              ┃     ┠──┨EP26 ┃              ┃EP15 ┠──┨     ┃              ┃        ┠──╆##┻━━┓
 13           ┃     #  #     ┃              ┃     ┃  ┃     ┃              ┃     ┃  ┃     ┃              ┃        ┃  #     ┃
              ┣━━━━━╉──╊━━━━━┫              ┣━━━━━╉──╊━━━━━┫              ┣━━━━━╉──╊━━━━━┫              ┃        ┠──┨Wass ┃
 14           ┃     #  ┃     ┃              ┃     ┃  #     ┃              ┃     ┃  #     ┃              ┃        ┃  ┃     ┃
              ┃EP33 ┠──┨EP34 ┃              ┃EP23 ┠──┨     ┃              ┃     ┠──┨     ┃              ┃  CAD   ┠──╊━━━━━┫
 15           ┃     ┃  #     ┃              ┃     #  ┃EP24 ┃              ┃EP13 ┃  ┃EP14 ┃              ┃        ┃  #Lager┃
              ┣━━━━━╉──╊━━━━━┫              ┣━━━━━╉──╊━━┓  ┃              ┃     ┠──┨     ┃              ┃        ┠──┨  ┏━━┛
 16           ┃     #  ┃     ┃              ┃     ┃  ┃  ┃  ┃              ┃     #  ┃     ┃              ┃        ┃  ┃  ┃
              ┃     ┠──┨     ┃              ┃     ┠──┨  ┗━━┫              ┣━━━━━╉──╊━━━━━┫              ┃        ┠──╊━━┛
 17           ┃EP31 ┃  #EP32 ┃              ┃EP21 ┃  ┃EP22 ┃              ┃     #  #     ┃              ┃        ┃  ┃
              ┃     ┠──┨     ┃  ┏━━┳━━━━━┓  ┃     ┠──┨     ┃  ┏━━━━━┳━━┓  ┃EP11 ┠──┨EP12 ┣━━┳━━━━━━━━┳━━┫     ┏━━╃──╊━━┳━━┳━━┳━━┳━━┳━━┳━━━━━┳━━━━━┓
 18           ┃     ┃  ┃     ┃  ┃  ┃     ┃  ┃     #  #     ┃  ┃     ┃  ┃  ┃     ┃  ┃     ┃  #        ┃  ┃     #  │  #T1┃  ┃  ┃  ┃  ┃  ┃     ┃     ┃
           ┏━━╋━━━━━╉──╄━━┯━━╇━━┫La┃L_W3b┃  ┣━━━━━╉──╄━━┯━━╇━━┫L_LR ┃HU┃  ┣━━━━━╉──╄━━┯━━╃──┨  Cafe  ┠──╄━━┯━━╃──┼──╄━━┫T2┃E1┃E2┃Se┃Ko┃Besp ┃GG┏━━┛
 19        ┃  ┃WC_W3#  │  │  │  #  ┃     ┃  ┃WC_W2#  │  │  │  #     ┃  ┃  ┃WC_W1┃  │  │  │  ┃        ┃  │  │  │  │  │  #  ┃  ┃  ┃  ┃  ┃     ┃  ┃
        ┏━━╃──╄━━┯##╃──┼──┼──┼──╄##╇━━┯##╇━━╇━━┯##╃──┼──┼──┼──╄━━┯━━╇##╇━━╇━━┯##╃──┼──┼──┼──╄━━┯━━┯##╃──┼──┼──┼──┼──┼──╄━━╇##╇##╇##╇##╇━━┯##╇##┫
 20     ┃  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │@ │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  ┃
        ┣##╈━━┷##╈##╈━━╅──╆━━┷━━┷━━╈##╈##┷━━╈━━┷##┷━━╅──╆━━┷##┷━━╈##┷━━┷━━╅──┼──┼──┼──┼──┼──┼──┼──┼──╆━━┷━━┷━━┷━━╈##╅──┼──╆━━╈##╈##╈##╈━━┷━━┷━━┛
 21     ┃  ┃     ┃  ┃  #  #        ┃  ┃     ┃        ┃  ┃        ┃        ┃  │  │  │  │  │  │  │  │  #           ┃  #  │  #Ad┃  ┃  ┃  ┃
        ┃X1┃EG37 ┃S1┃KU┠──┨  PRR   ┃29┃ MT  ┃  ROB   ┠──┨  EDV2  ┃  EDV1  ┣##╈##╈━━╅──┼──┼──┼──┼──╆##┛           ┃S2┠──┼──╊━━┫L ┃Ar┃LB┃
 22     ┃  ┃     ┃  ┃  ┃  ┃        ┃  ┃     ┃        ┃  ┃        ┃        ┃Ps┃12┃  ┃  │  │  │  │  ┃Konferenzsaal ┃  ┃  │  #WU┃  ┃  ┃  ┃
        ┗━━┻━━━━━┻━━┻━━┻━━┻━━━━━━━━┻━━┻━━━━━┻━━━━━━━━┻━━┻━━━━━━━━┻━━━━━━━━┻━━┻━━╋━━╃──┼──┼──┼──╆━━┻━━━━━━━━━━━━━━┻━━┻━━┷━━┻━━┻━━┻━━┻━━┛
 23                                                                             ┃  │  │  │  │  ┃
                                                                                ┠──╆━━┷##╈━━┷━━┛
 24                                                                             ┃  ┃ U13 ┃
                                                                          ┏━━┯━━╃──┨  ┏━━┛
 25                                                                       ┃  │  │  #  ┃
                                            ┏━━━━━┳━━━━━┳━━━━━┳━━┳━━┳━━┳━━╃──┼──╆##┻━━┫
 26                                         ┃ U14 ┃ U15 ┃ U16 ┃17┃19┃18┃  │  │  ┃ U20 ┃
                                            ┗━━┳##╇##┯━━╇##┯━━╇##╇##╇##╃──╆━━╅──╄━━┓  ┣━━┓
 27                                            ┃  │  │  │  │  │  │  │  │  #21┃  │  ┃  #23┃
                                         ┏━━━━━┻━━╅──╆##┷━━┷━━┷━━╈━━╈##╈##╋━━┻##╅──╄##╋━━┻━━┓
 28                                      ┃        ┃  #           ┃  ┃22┃  ┃     ┃  │  ┃ U24 ┃
                                         ┃  U25   ┠──╊━━┓ U26 ┏━━┛  ┗━━┻━━┫ U27 ┣##╅──╄##┳━━┻━━┓
 29                                      ┃        #  #U9┃     ┃           ┃     ┃  ┃  │  # U28 ┃
                                         ┣━━━━━━━━╉──╊━━┻━━┳━━┛           ┗━━┳━━┛  ┣##╅──╄##┳━━┻━━┓
 30                                      ┃        ┃  ┃     ┃                 ┃ U30 ┃  ┃  │  ┃ U32 ┃
                                         ┃  U31   ┠──┨ U33 ┃                 ┗━━┳━━┛  ┣##╅──╄##┓  ┗━━┓
 31                                      ┃        #  #     ┃                    ┃ U34 ┃  #  │  ┃     ┃
                                         ┣━━━━━━━━╉──╊━━━━━┫                    ┗━━┳━━┛  ┣━━╅──╄━━┳━━┛
 32                                      ┃        ┃  ┃     ┃                       ┃ U35 ┃  ┃  │  ┃
                                         ┃        ┠──┨     ┃                       ┗━━┳━━┛  ┗##╈━━┛
 33                                      ┃        #  ┃ U36 ┃                          ┃  U37   ┃
                                         ┃        ┠──┨     ┃                          ┗━━┓  ┏━━┛
 34                                      ┃  U38   ┃  #     ┃                             ┃  ┃
                                         ┃        ┠──╊━━━━━┫                             ┗━━┛
 35                                      ┃        ┃  ┃     ┃
                                         ┃     ┏━━╃──┨ U39 ┃
 36                                      ┃     ┃  │  #     ┃
                                         ┣━━━━━╉──╆##┻━━━━━┫
 37                                      ┃     #  ┃        ┃
                                         ┃ U41 ┣━━┻━━┓ U40 ┃
 38                                      ┃     ┃     ┃     ┃
                                         ┗━━━━━┛     ┗━━━━━┛
 39

```

## Obergeschoss (OG)

```text
        N
        ▲
   W ◄  ┼  ► O
        ▼
        S

      00 01 02 03 04 05 06 07 08 09 10 11 12 13 14 15 16 17 18 19 20 21 22 23 24 25 26 27 28 29 30 31 32 33 34 35 36 37 38 39 40 41 42 43 44 45 46
              ┏━━━━━┓  ┏━━┓  ┏━━━━━┳━━━━━━━━┳━━━━━┳━━┯━━┳━━━━━━━━┳━━━━━━━━┳━━━━━━━━┳━━┯━━┳━━━━━┳━━━━━━━━┳━━━━━┓                 ┏━━┓
  0           ┃     ┃  ┃  ┃  ┃OG32 ┃        ┃     ┃  │  ┃        ┃        ┃        ┃  │  ┃     ┃        ┃     ┃                 ┃CL┃
              ┃OG36 ┗━━╉──╊━━┛  ┏━━┛  OG30  ┃OG28 ┠──┼──┨  EDV5  ┃  OG22  ┃  OG20  ┠──┼──┨OG16 ┃  OG14  ┃OG12 ┗━━┳━━┳━━━━━┳━━━━━┻##╋━━━━━━━━━━━┓
  1           ┃        ┃  ┃     ┃           ┃     #  │  ┃        ┃        ┃        #  │  #     ┃        ┃        ┃N1┃ ChS ┃Chem_Lab┃ NSCS_Lab  ┃
        ┏━━┯━━╇##┯━━┯━━╃──╄##┯━━╇━━┯##┯━━┯━━╇━━┯##╃──┼──╄━━┯##┯━━╇##┯━━┯━━╇##┯━━┯━━╃──┼──╄━━┯##╇##┯━━┯━━╇##┯━━┯━━╇##╇━━┯##╇━━┯##┯━━╇━━┯━━┯##┳━━┛
  2     ┃  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  ┃
     ┏━━┻##╈━━┷##╅──┼──┼──╆##┷━━╈━━┷##┷━━┷━━╈##╅──┼──┼──╆##┷━━┷━━╈##┷━━┷━━╅──┼──┼──┼──┼──╆━━┷##┷━━╈━━┷━━┷━━┷##╈##╈##╅──╆##╈━━┷##┷━━┷━━╈━━┷━━┛
  3  ┃L_S3 ┃     ┃  │  │  #     ┃           ┃  #  │  │  ┃        ┃        ┃  │  │  │  │  ┃        ┃           ┃T1┃  ┃  #01┃           ┃
     ┗━━┓  ┃L_S4 ┣##╈━━┷━━┫CABS ┃   OG29    ┃Sv┣##╈##╈##┫  EDV4  ┃  EDV3  ┣##╈##╈━━╅──╆━━┛        ┃    Bib    ┗━━┫T2┠──╊━━┫  Physik   ┃
  4     ┃  ┃     ┃35┃     ┃     ┃           ┃  ┃04┃02┃05┃        ┃        ┃GS┃03┃  ┃  ┃           ┃              ┃  #  #06┃           ┃
        ┗━━┻━━━━━┻━━┛     ┗━━━━━┻━━━━━━━━━━━┻━━┻━━┻━━┻━━┻━━━━━━━━┻━━━━━━━━┻━━┻━━┛  ┣━━┛  U07   ┏━━┻━━━━━━━━━━━━━━┻━━┻━━┻━━┻━━━━━━━━━━━┛
  5                                                                                ┃           ┃
                                                                                   ┗━━┓     ┏━━┛
  6                                                                                   ┃     ┃
                                                                                      ┗━━━━━┛
  7

```
