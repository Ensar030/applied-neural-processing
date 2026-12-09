---
navigation:
  parent: neural/neural-index.md
  title: Neural Planning Terminal
  icon: aenpu:neural_planning_terminal
  position: 40
categories:
- neural processing
item_ids:
- aenpu:neural_planning_terminal
---

# Neural Planning Terminal

<ItemImage id="aenpu:neural_planning_terminal" scale="4" />

The Neural Planning Terminal is a cable part like the other [terminals](ae2:items-blocks-machines/terminals.md). It
needs a [channel](ae2:ae2-mechanics/channels.md). It shows the full recipe tree of a target and encodes **one normal
AE2 pattern per step**. The window has no player inventory, so the tree gets the room.

<Recipe id="aenpu:crafting/neural_planning_terminal" />

## Choosing a target

* Click the **Target** slot to search for an item, or drag an item, fluid or gas from JEI onto it.
* Type the amount into the box next to it.
* With JEI you can press R or U on a node of the tree to look it up in JEI.

## The tree

The target sits at the top and its ingredients branch out below it. Each card shows the machine that makes it, and the
number on each line is the amount that branch needs. Ingredients used in several places appear several times, but
each step is still encoded only once.

Drag the empty area to move the view. Scroll to switch between **cards** and the compact **overview**.

The colour of a card tells you what happens to it:

| State | Meaning |
|---|---|
| Crafted | Made by a step of this plan |
| Raw material | Not crafted: no recipe, or an ore, raw material, ingot or gem |
| Has pattern | The network already has a pattern for it, so no new one is made |
| In stock | Taken from the network's storage |
| Stopped | You stopped the tree here; it counts as a raw material |
| No recipe | Nothing known can make it |

Click a card to select it. A selected card offers:

* **◀ n/m ▶** to switch between the recipes that make it.
* **Stop** to end the tree here, and the **arrow** to expand it again.
* **Variant** when an ingredient accepts several items (a tag). Processing patterns need one exact item, so you
  choose which.

Right-click a card to collapse or show its branch. Hover a card to see the recipe as JEI draws it. Very large trees
collapse repeated branches on their own.

## Toolbar

* **Use existing patterns**: steps the network can already craft are not planned again.
* **Take from storage**: ingredients that are in storage end the tree there.
* **Fit tree to view**
* **Zoom**: cards or overview

## Encoding

The sidebar lists the patterns the plan needs, the raw materials with what you have in stock, and warnings.

**Encode (N)** takes N <ItemLink id="ae2:blank_pattern" />s from the network. If there are not enough, nothing is
encoded and nothing is used up. Steps that already sit in a pattern provider are skipped.

The new patterns go into the **Output** stack (up to 1024). Click it to take the top pattern, or shift-click to move it
into your inventory. The stack is saved with the terminal and dropped when you break it.

Put the patterns into normal <ItemLink id="ae2:pattern_provider" />s. To keep the whole tree in one item, use the
<ItemLink id="aenpu:neural_encoding_terminal" /> instead.
