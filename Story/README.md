# Textadventure Story

## IMPORTANT 

For the teams that need information about what they need from us, under [`Prerequisits/Features.md`](./Prerequisites/Features.md) are all the thought of concept that we use in the story. 

If there's changes in terminology, something is not possible, something is in place that does a similar job or there's simply a question, please contact us.

**We can't help you if you don't tell us in detail what you need from us.**

## Structure

```sh
.
├── README.md
├── Characters
│   ├── Form_Teacher_Table.md
│   ├── CL
│   │   ├── Character_traits.md
│   │   └── Schedule.md
│   ├── GG
│   │   ├── Character_traits.md
│   │   └── Schedule.md
│   ├── GU
│   │   ├── Character_traits.md
│   │   └── Schedule.md
│   ├── HU
│   │   ├── Character_traits.md
│   │   └── Schedule.md
│   ├── KU
│   │   ├── Character_traits.md
│   │   └── Schedule.md
│   ├── LR
│   │   ├── Character_traits.md
│   │   └── Schedule.md
│   ├── Rosie
│   │   └── Character_traits.md
│   ├── SC
│   │   ├── Character_traits.md
│   │   └── Schedule.md
│   └── WL
│       ├── Character_traits.md
│       └── Schedule.md
├── Main_Plot
│   └── Notes.md
├── Prerequisites
│   └── Features.md
├── content-yaml
│   ├── README.md
│   ├── actions.yaml
│   ├── dialogs.yaml
│   ├── events.yaml
│   ├── items.yaml
│   ├── npcs.yaml
│   ├── objects.yaml
│   ├── quests.yaml
│   ├── recipes.yaml
│   ├── rooms.yaml
│   ├── schedules.yaml
│   └── world.yaml
└── map
    ├── Map.md
    ├── grid_map_sketch.md
    ├── map.pdf
    └── roomlist.md
```

`map/Map.md` is the live source for the in-game ASCII map display. Keep the EG
and OG diagrams in fenced text blocks under their floor headings and follow the
grid style in `grid_map_sketch.md` (EG reference: lines 34–115). The backend
serves the current file contents to the map panel; an open panel refreshes every
two seconds. This changes presentation only; playable tiles and exits remain in
`content-yaml/rooms.yaml`.

## TODOS

- [x] Base story idea
- [ ] Map
  - [x] sketch
- [ ] Chapter 1 sketches
  - [x] base story sketch
  - [ ] objects
  - [ ] items / recipes
  - [x] teachers (npc's)
  - [x] schedule 
  - [ ] Quests
  - [ ] Dialog
    - [ ] content flow
    - [ ] fleshed out text
- [ ] Chapter 1 yaml's
  - [ ] base story
  - [ ] objects
  - [ ] items / recipes
  - [x] teachers (npcs)
  - [x] schedule 
  - [ ] Quests
  - [ ] Dialog
    - [ ] content flow
    - [ ] fleshed out text
