---
navigation:
  parent: neural/neural-index.md
  title: Neural Encoding Terminal
  icon: aenpu:neural_encoding_terminal
  position: 50
categories:
- neural processing
item_ids:
- aenpu:neural_encoding_terminal
---

# Neural Encoding Terminal

<ItemImage id="aenpu:neural_encoding_terminal" scale="4" />

The Neural Encoding Terminal works exactly like the <ItemLink id="aenpu:neural_planning_terminal" />: same tree, same
controls. Instead of many patterns it encodes **one <ItemLink id="aenpu:neural_pattern" />** that holds every step of
the plan.

<Recipe id="aenpu:crafting/neural_encoding_terminal" />

## Encoding

**Encode** takes one <ItemLink id="aenpu:blank_neural_pattern" /> from the network. The finished Neural Pattern goes
into the **Output** slot; click it to take it, or shift-click to move it into your inventory.

A Neural Pattern holds up to 256 steps. If the plan needs more, stop some branches or let existing patterns and
stock cover them.

## Editing a Neural Pattern

Right-click the terminal with a Neural Pattern in your hand. The pattern goes into the terminal's pattern slot and its
plan opens in the tree. Change recipes, the amount or stopped branches, then press **Re-encode**. The loaded pattern is
updated in place and needs no new blank. Take it out of the slot when you are done.
